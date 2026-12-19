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
		UpgradeTooltipHelper.append(stack, tooltip, "storage", getTier());
	}
}
