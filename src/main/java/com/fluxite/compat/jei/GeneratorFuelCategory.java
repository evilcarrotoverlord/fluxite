package com.fluxite.compat.jei;

import com.fluxite.FluxiteMod;
import com.fluxite.registry.ModItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** JEI category listing every furnace-burnable fuel the generator accepts, with its burn time
 *  (furnace units -> seconds) and the total FE it produces at the 40 FE/t base. Build a simple
 *  input-slot + text layout; there's no custom GUI art for it yet. */
public class GeneratorFuelCategory implements IRecipeCategory<GeneratorFuelRecipe> {

    public static final RecipeType<GeneratorFuelRecipe> RECIPE_TYPE =
            RecipeType.create(FluxiteMod.MODID, "generator_fuel", GeneratorFuelRecipe.class);

    private static final int BG_WIDTH = 150;
    private static final int BG_HEIGHT = 56;
    private static final int INPUT_X = 8;
    private static final int INPUT_Y = 20;
    private static final int TEXT_X = 34;
    private static final int TEXT_Y = 20;

    private final IDrawable background;
    private final IDrawable icon;

    public GeneratorFuelCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(BG_WIDTH, BG_HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(ModItems.GENERATOR.get()));
    }

    @Override
    public RecipeType<GeneratorFuelRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.fluxite.fluxite_generator");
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
    public void setRecipe(IRecipeLayoutBuilder builder, GeneratorFuelRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, INPUT_Y).addItemStack(recipe.stack());
    }

    @Override
    public void draw(GeneratorFuelRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        guiGraphics.drawString(font, Component.literal(recipe.fePerTick() + " FE/t"), TEXT_X, TEXT_Y, 0xFFFFFF, false);
        guiGraphics.drawString(font, Component.literal("Burn: " + secondsText(recipe.burnTicks()) + " s"),
                TEXT_X, TEXT_Y + 9, 0xFFD9A35F, false);
        guiGraphics.drawString(font, Component.literal("Total: " + feText(recipe.totalFe()) + " FE"),
                TEXT_X, TEXT_Y + 18, 0xFFFFFF, false);
    }

    /** Furnace burn units -> seconds, kept to one decimal when not a whole number. */
    private static String secondsText(int burnTicks) {
        if (burnTicks % 20 == 0) {
            return String.valueOf(burnTicks / 20);
        }
        return String.format("%.1f", burnTicks / 20.0);
    }

    /** Compact k/M formatting for the FE totals. */
    private static String feText(long fe) {
        if (fe >= 1_000_000) {
            return String.format("%.0fM", fe / 1_000_000.0);
        }
        if (fe >= 10_000) {
            return String.format("%.0fk", fe / 1000.0);
        }
        return String.valueOf(fe);
    }
}