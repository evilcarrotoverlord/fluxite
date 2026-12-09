package com.fluxite.block;

import com.fluxite.data.OreYield;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Map;

/**
 * The Ore Assembler's non-ore inputs: a few blocks that GROW a product rather than being an ore
 * that grows more of itself.
 *
 * <p>Like every other input, the block put in the slot is a SEED and is never consumed. A glowstone
 * block sits in the slot and the machine grows glowstone dust out of it over and over; an amethyst
 * block grows amethyst shards; a sculk catalyst grows more catalysts. Nothing is eaten, so
 * removing one after the fact costs nothing and there is no duplication anywhere in this table.
 *
 * <p>They are priced at nether quartz rather than given numbers of their own, so they inherit
 * whatever the loaded datapack says quartz is worth instead of quietly drifting from it.
 */
public final class OreAssemblerGrowth {

    /** What one completed cycle yields. {@code count} is per cycle, not a stack total. */
    public record Product(Item output, int count) {}

    /** The three growing inputs, and what each one produces. */
    private static final Map<Item, Product> TABLE = Map.of(
            Items.GLOWSTONE, new Product(Items.GLOWSTONE_DUST, 4),
            Items.AMETHYST_BLOCK, new Product(Items.AMETHYST_SHARD, 4),
            Items.SCULK_CATALYST, new Product(Items.SCULK_CATALYST, 1));

    private OreAssemblerGrowth() {}

    /** What {@code stack} grows into, or null if it is not one of these inputs. */
    public static Product productFor(ItemStack stack) {
        if (stack.isEmpty()) return null;
        return TABLE.get(stack.getItem());
    }

    /** Whether {@code stack} is one of the growing inputs. */
    public static boolean isGrown(ItemStack stack) {
        return !stack.isEmpty() && TABLE.containsKey(stack.getItem());
    }

    /** Every growing input as an item stack, for the JEI page. */
    public static java.util.List<ItemStack> all() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>(TABLE.size());
        for (Item item : TABLE.keySet()) out.add(new ItemStack(item));
        return out;
    }

    /**
     * The ore these are priced against, returned as a block so the caller can price it with
     * {@link OreYield} exactly as it prices any real ore. Falls back to quartz if a pack has
     * somehow removed it from worldgen, rather than leaving the machine with no rate at all.
     */
    public static Block priceReference() {
        return Blocks.NETHER_QUARTZ_ORE;
    }
}