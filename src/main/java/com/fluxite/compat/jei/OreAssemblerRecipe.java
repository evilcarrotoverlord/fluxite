package com.fluxite.compat.jei;

import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.data.OreYield;
import net.minecraft.world.item.ItemStack;

/**
 * One ore the Ore Assembler can grow, built at runtime by walking the {@code c:ores} tag and
 * pricing each entry with {@link OreYield}.
 *
 * <p>The total shown is the stock figure. Speed upgrades shorten the cycle but also raise the
 * draw faster than they shorten it (see the block entity's speedPowerMultiplier), so an upgraded
 * machine costs more per ore; efficiency upgrades cut it back down, to the floor the machine
 * enforces.
 */
public record OreAssemblerRecipe(ItemStack ore, int yieldPerTick, int cycleTicks, long totalFe) {

    /** Builds an entry for an ore that actually generates something, or null if it doesn't. */
    public static OreAssemblerRecipe of(ItemStack ore, OreYield.Info info) {
        if (!info.valid()) return null;
        int ticks = Math.max(1, (int) Math.round(OreYield.PROGRESS_TARGET / (double) info.perTick()));
        long total = ticks * OreAssemblerBlockEntity.BASE_ENERGY_PER_TICK;
        return new OreAssemblerRecipe(ore, info.perTick(), ticks, total);
    }
}