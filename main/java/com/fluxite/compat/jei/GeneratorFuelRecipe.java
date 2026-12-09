package com.fluxite.compat.jei;

import com.fluxite.block.GeneratorBlockEntity;
import net.minecraft.world.item.ItemStack;

/** One burnable item that the Fluxite Generator can consume, built at runtime from the same
 *  furnace-fuel map the machine burns from. The generator consumes `burnTicks` furnace units at
 *  a fixed 40 FE/t base; power upgrades raise the rate while shortening the burn, so the total
 *  FE per fuel is constant. */
public record GeneratorFuelRecipe(ItemStack stack, int burnTicks) {

    public long fePerTick() {
        return GeneratorBlockEntity.BASE_GEN_PER_TICK;
    }

    public long totalFe() {
        return burnTicks * GeneratorBlockEntity.BASE_GEN_PER_TICK;
    }
}