package com.fluxite.item;

import com.fluxite.data.UpgradeTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Ability item for Fluxite Drone - see FluxiteDroneAbility for the actual behavior. Caps at the
 *  module stack cap (see AbilityModuleItem) so a sizable drone stack can be kept in one slot. */
public class FluxiteDroneItem extends AbilityModuleItem {

    public FluxiteDroneItem(Properties properties) {
        super(properties, UpgradeTiers.ABILITY_MODULE_MAX_STACK);
    }

    @Override
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fluxite.tooltip.drone_1"));
        tooltip.add(Component.translatable("fluxite.tooltip.drone_2"));
    }
}