package com.fluxite.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Upgraded Dyson Laser Control Module, crafted around an ordinary one by
 *  {@link com.fluxite.recipe.AdvancedDysonModuleRecipe}.
 *
 *  <p>Everything the basic module does, unchanged: same {@link com.fluxite.ability.OrbitalLaserAbility},
 *  same single expansion slot, same upgrades, same destruction/damage modes. The one difference is
 *  what happens when there is no sun to fire from.
 *
 *  <p>The basic module simply refuses - {@code ServerPayloadHandler} fails the shot with
 *  {@code SUN_TOO_LOW}. This one buys its way out of that. When the sun is unusable (wrong
 *  dimension, below the horizon, or something solid in the way) it opens a portal into the sky
 *  above the target instead and fires straight down from there. That costs
 *  {@link #PORTAL_EXTRA_CORE_COST} FE more out of the Fluxite Core than an ordinary pull of the
 *  trigger, so the flat core draw goes from {@link com.fluxite.ability.OrbitalLaserAbility#CORE_COST}
 *  to {@link #portalCoreCost()}. The laser energy drawn from the orbital network is unaffected -
 *  the portal replaces the sun, it does not make the shot cheaper.
 *
 *  <p>Same stack-cap constructor as the basic module, and for the same reason: the core sizes a
 *  module's upgrade row off its max stack size. */
public class AdvancedDysonModuleItem extends AbilityModuleItem {

    /** Extra FE the core pays to conjure a sky portal instead of firing from a missing sun -
     *  100 MFE, on top of the module's normal {@code CORE_COST}, making 102 MFE for the shot. */
    public static final long PORTAL_EXTRA_CORE_COST = 100_000_000L;

    /** One stack - identical budget to the basic module, see DysonLaserControlModuleItem. */
    private static final int EXPANSION_STACK_CAP = 64;
    /** One slot, same as the basic module: the beam reads a single stack of power upgrades. */
    private static final int EXPANSION_SLOTS = 1;

    public AdvancedDysonModuleItem(Properties properties) {
        super(properties, EXPANSION_STACK_CAP, EXPANSION_SLOTS);
    }

    /** True when this stack is the upgraded module rather than the basic one. */
    public static boolean isAdvanced(ItemStack stack) {
        return stack != null && stack.getItem() instanceof AdvancedDysonModuleItem;
    }

    @Override
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fluxite.tooltip.orbital_laser_hint"));
        tooltip.add(Component.translatable("fluxite.tooltip.advanced_dyson_portal"));
        tooltip.add(Component.translatable("fluxite.tooltip.advanced_dyson_portal_cost",
                com.fluxite.energy.FeFormat.format(PORTAL_EXTRA_CORE_COST)));
    }
}
