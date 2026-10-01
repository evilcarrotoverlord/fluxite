package com.fluxite.item;

import com.fluxite.data.AbilityModuleData;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Base for ability module items (Drone/Warp/Blink Strike). Each one carries its own
 *  {@link AbilityModuleData} component with its 3 upgrade slots; the Ability Core copies those
 *  into/out of its expansion slots when the module is placed/removed. Subclasses append their
 *  own flavour lines via {@link #appendModuleHoverText}. Most modules keep the default non-
 *  stacking behaviour, but some (Warp/Drone) override the stack size via the extra constructor. */
public abstract class AbilityModuleItem extends Item {

    public AbilityModuleItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public AbilityModuleItem(Properties properties, int maxStack) {
        super(properties.stacksTo(maxStack));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        AbilityModuleData data = stack.get(ModDataComponents.ABILITY_MODULE_DATA.get());
        if (data != null) {
            long saved = data.items().stream().filter(itemStack -> !itemStack.isEmpty()).count();
            if (saved > 0) {
                tooltip.add(Component.translatable("fluxite.tooltip.module_saved", saved));
            }
        }
        appendModuleHoverText(stack, context, tooltip, flag);
    }

    /** Ability-specific hover lines (e.g. Drone/Warp/Blink instructions). */
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {}
}