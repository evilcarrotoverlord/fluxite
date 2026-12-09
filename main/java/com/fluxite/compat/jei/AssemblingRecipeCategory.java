package com.fluxite.compat.jei;

import com.fluxite.FluxiteMod;
import com.fluxite.recipe.AssemblingRecipe;
import com.fluxite.registry.ModItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;

/** Draws an AssemblingRecipe in the same octagon layout FluxiteAssemblerMenu uses: 8 inputs
 *  around a centre output. There's no custom GUI art for this yet, so the background is a plain
 *  drawable - swap in real art here if it gets added.
 *
 *  Written against the JEI API for MC 1.21.1 rather than compiled against it: if JEI integration
 *  doesn't appear (or crashes on load), start here. */
public class AssemblingRecipeCategory implements IRecipeCategory<AssemblingRecipe> {

    public static final RecipeType<AssemblingRecipe> RECIPE_TYPE =
            RecipeType.create(FluxiteMod.MODID, "assembling", AssemblingRecipe.class);

    private static final int CENTER_X = 44;
    private static final int CENTER_Y = 44;
    private static final int RADIUS = 32;
    private static final double[] SLOT_ANGLES_DEG = {90, 45, 0, -45, -90, -135, 180, 135};

    private final IDrawable background;
    private final IDrawable icon;

    public AssemblingRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(120, 90);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(ModItems.FLUXITE_ASSEMBLER.get()));
    }

    @Override
    public RecipeType<AssemblingRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.fluxite.fluxite_assembler");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AssemblingRecipe recipe, IFocusGroup focuses) {
        List<Ingredient> ingredients = recipe.ingredients();
        for (int i = 0; i < ingredients.size() && i < 8; i++) {
            double rad = Math.toRadians(SLOT_ANGLES_DEG[i]);
            int sx = CENTER_X + (int) Math.round(RADIUS * Math.cos(rad)) - 8;
            int sy = CENTER_Y - (int) Math.round(RADIUS * Math.sin(rad)) - 8;
            builder.addSlot(RecipeIngredientRole.INPUT, sx, sy)
                    .addIngredients(ingredients.get(i));
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, CENTER_X - 8, CENTER_Y - 8)
                .addItemStack(recipe.result());
    }
}
