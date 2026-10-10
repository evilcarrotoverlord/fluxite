package com.fluxite.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Ability module for the Dyson Laser Control Module - the socketed half of the orbital laser,
 *  see OrbitalLaserAbility for the width formula and ClientOrbitalLaserInput for the key.
 *
 *  <p>Uses the stack-cap constructor because AbilityItemStackHandler sizes a module's expansion
 *  row off the module's own max stack size: capping the module at 1 (the usual unique-module
 *  default) would also cap its row at a single power upgrade. A full stack is what lets the row
 *  hold the one stack of power upgrades the beam's max width is scaled by. */
public class DysonLaserControlModuleItem extends AbilityModuleItem {

    /** One stack - the budget the core gives this module's expansion upgrades. */
    private static final int EXPANSION_STACK_CAP = 64;

    public DysonLaserControlModuleItem(Properties properties) {
        super(properties, EXPANSION_STACK_CAP);
    }

    @Override
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fluxite.tooltip.orbital_laser_hint"));
    }
}