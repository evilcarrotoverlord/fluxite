package com.fluxite.item;

import com.fluxite.data.UpgradeTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class EfficiencyUpgradeItem extends BaseUpgradeItem {

    public EfficiencyUpgradeItem(int tier, Properties properties) {
        super(tier, properties.stacksTo(UpgradeTiers.EFFICIENCY_MAX_STACK[tier]));
    }

    @Override
    protected void appendUpgradeTooltip(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int percent = UpgradeTiers.EFFICIENCY_PERCENT_PER_ITEM[getTier()];
        tooltip.add(Component.translatable("fluxite.tooltip.efficiency_upgrade", percent));
        tooltip.add(Component.literal("Max useful stack: " + UpgradeTiers.EFFICIENCY_MAX_STACK[getTier()]));
        String line = UpgradeTooltipHelper.machineSpecificLine("efficiency");
        if (line != null) tooltip.add(Component.literal(line));
    }
}
