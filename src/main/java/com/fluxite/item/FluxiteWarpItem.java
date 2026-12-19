package com.fluxite.item;

import com.fluxite.data.UpgradeTiers;
import com.fluxite.data.WarpTargetData;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/** Ability item for Fluxite Warp - see FluxiteWarpAbility for the actual behavior. Caps at a
 *  16-stack (see AbilityModuleItem), so a FULL stack of warp modules in the core's ability slot
 *  is what unlocks cross-dimension warping.
 *
 *  <p>Single expansion slot: warp reads one upgrade and has nothing to gain from the core's other
 *  two, so they are hidden and locked for this module. */
public class FluxiteWarpItem extends AbilityModuleItem {

    private static final int EXPANSION_SLOTS = 1;

    public FluxiteWarpItem(Properties properties) {
        super(properties, UpgradeTiers.ABILITY_MODULE_MAX_STACK, EXPANSION_SLOTS);
    }

    @Override
    protected String tooltipKind() {
        return "module_warp";
    }
}