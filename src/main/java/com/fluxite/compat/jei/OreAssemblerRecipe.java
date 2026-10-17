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

    /** How many ore blocks one completed cycle yields.
     *
     *  <p>Exactly one: a full progress bar is the output, so a cycle's cost belongs to a single
     *  block. Kept as a named constant rather than folded into {@link #totalFe} so the per-ore
     *  figure stays honest if the machine ever yields more than one per cycle. */
    public static final int ORES_PER_CYCLE = 1;

    /** Builds an entry for an ore that actually generates something, or null if it doesn't. */
    public static OreAssemblerRecipe of(ItemStack ore, OreYield.Info info) {
        if (!info.valid()) return null;
        int ticks = Math.max(1, (int) Math.round(OreYield.PROGRESS_TARGET / (double) info.perTick()));
        long total = ticks * OreAssemblerBlockEntity.BASE_ENERGY_PER_TICK;
        return new OreAssemblerRecipe(ore, info.perTick(), ticks, total);
    }

    /** FE to grow a single block of this ore - the number that actually lets you compare one ore
     *  against another, which a raw cycle total does not. */
    public long fePerOre() {
        return totalFe / ORES_PER_CYCLE;
    }

    /** Steady-state draw while the machine is running this ore, before any upgrades. */
    public long fePerTick() {
        return OreAssemblerBlockEntity.BASE_ENERGY_PER_TICK;
    }
}