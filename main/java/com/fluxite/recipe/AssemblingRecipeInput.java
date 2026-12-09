package com.fluxite.recipe;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/** The Assembler's 8 input slots, handed to recipe matching. Recipes are shapeless: only
 *  which items are present matters, not position. */
public record AssemblingRecipeInput(NonNullList<ItemStack> items) implements RecipeInput {

    @Override
    public ItemStack getItem(int index) {
        return index >= 0 && index < items.size() ? items.get(index) : ItemStack.EMPTY;
    }

    @Override
    public int size() {
        return items.size();
    }

    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }
}
