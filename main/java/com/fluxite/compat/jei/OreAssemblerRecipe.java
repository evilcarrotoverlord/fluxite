package com.fluxite.compat.jei;

import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.block.OreAssemblerGrowth;
import com.fluxite.data.OreYield;
import net.minecraft.world.item.ItemStack;

/**
 * One thing the Ore Assembler can produce, built at runtime by walking the {@code c:ores} tag and
 * pricing each entry with {@link OreYield}, plus the handful of crushable blocks it also accepts.
 *
 * <p>Two shapes share this record because JEI shows them identically. A normal ore is its own
 * result - the seed is reusable and a completed bar yields one more block of the same thing. A
 * crushable is not: the block is the ingredient and the result is a different item in a stack of
 * four, which is what {@link #result()} exists to describe. Everything costed here is the stock
 * figure; speed upgrades shorten the cycle but raise the draw faster than they shorten it, so an
 * upgraded machine costs more per item, and efficiency cuts it back to the machine's floor.
 */
public record OreAssemblerRecipe(ItemStack ore, ItemStack result, int yieldPerTick, int cycleTicks,
                                 long totalFe) {

    /** Builds an entry for an ore that actually generates something, or null if it doesn't. */
    public static OreAssemblerRecipe of(ItemStack ore, OreYield.Info info) {
        if (!info.valid()) return null;
        int ticks = Math.max(1, (int) Math.round(OreYield.PROGRESS_TARGET / (double) info.perTick()));
        long total = ticks * OreAssemblerBlockEntity.BASE_ENERGY_PER_TICK;
        ItemStack produced = ore.copy();
        produced.setCount(1);
        return new OreAssemblerRecipe(ore, produced, info.perTick(), ticks, total);
    }

    /** Builds an entry for a growing input, priced against nether quartz like the machine runs it. */
    public static OreAssemblerRecipe grown(ItemStack input, OreYield.Info info) {
        if (info == null || !info.valid()) return null;
        OreAssemblerGrowth.Product product = OreAssemblerGrowth.productFor(input);
        if (product == null) return null;
        int ticks = Math.max(1, (int) Math.round(OreYield.PROGRESS_TARGET / (double) info.perTick()));
        long total = ticks * OreAssemblerBlockEntity.BASE_ENERGY_PER_TICK;
        return new OreAssemblerRecipe(input, new ItemStack(product.output(), product.count()),
                info.perTick(), ticks, total);
    }

    /** FE to produce one block of the RESULT - the figure that lets two entries be compared, which
     *  a cycle total does not: one cycle grows one ore but grows four glowstone dust. */
    public long fePerOre() {
        return totalFe / Math.max(1, result.getCount());
    }

    /** Steady-state draw while the machine is running this, before any upgrades. */
    public long fePerTick() {
        return OreAssemblerBlockEntity.BASE_ENERGY_PER_TICK;
    }
}