package com.fluxite.item;

import com.fluxite.data.UpgradeTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class StorageUpgradeItem extends BaseUpgradeItem {

    public StorageUpgradeItem(int tier, Properties properties) {
        super(tier, properties.stacksTo(UpgradeTiers.STORAGE_MAX_STACK));
    }

    @Override
    protected void appendUpgradeTooltip(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        long single = UpgradeTiers.storageForStack(getTier(), 1);
        long mult = UpgradeTiers.STORAGE_MULT[getTier()];
        tooltip.add(Component.translatable("fluxite.tooltip.storage_upgrade"));
        tooltip.add(Component.literal(single + " FE base; stacking compounds by x" + mult));
        String line = UpgradeTooltipHelper.machineSpecificLine("storage");
        if (line != null) tooltip.add(Component.literal(line));
    }
}
