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
 *  hold the one stack of power upgrades the beam's max width is scaled by.
 *
 *  <p>That stack is one stack, not three slots, so this module declares a single expansion slot and
 *  the core hides and locks the other two for it. */
public class DysonLaserControlModuleItem extends AbilityModuleItem {

    /** One stack - the budget the core gives this module's expansion upgrades. */
    private static final int EXPANSION_STACK_CAP = 64;
    /** The beam reads a single stack of power upgrades; extra slots would be dead weight. */
    private static final int EXPANSION_SLOTS = 1;

    public DysonLaserControlModuleItem(Properties properties) {
        super(properties, EXPANSION_STACK_CAP, EXPANSION_SLOTS);
    }

    @Override
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fluxite.tooltip.orbital_laser_hint"));
    }
}