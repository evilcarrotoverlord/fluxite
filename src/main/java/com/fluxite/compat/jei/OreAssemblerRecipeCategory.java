package com.fluxite.compat.jei;

import com.fluxite.FluxiteMod;
import com.fluxite.registry.ModItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.Font;

/**
 * Every ore the Ore Assembler will grow, priced at its no-upgrade rate.
 *
 * <p>Same plain-drawable layout as the generator fuel page: the ore as the seed input, with its
 * yield, cycle time and FE cost spelled out underneath.
 */
public class OreAssemblerRecipeCategory implements IRecipeCategory<OreAssemblerRecipe> {

    public static final RecipeType<OreAssemblerRecipe> RECIPE_TYPE =
            RecipeType.create(FluxiteMod.MODID, "ore_assembler", OreAssemblerRecipe.class);

    private static final int INPUT_X = 6;
    private static final int INPUT_Y = 6;
    private static final int TEXT_X = 6;
    private static final int TEXT_Y = 32;

    private final IDrawable background;
    private final IDrawable icon;

    public OreAssemblerRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(120, 62);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(ModItems.ORE_ASSEMBLER.get()));
    }

    @Override
    public RecipeType<OreAssemblerRecipe> getRecipeType() {
        return RECIPE_TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.fluxite.ore_assembler");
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
    public void setRecipe(IRecipeLayoutBuilder builder, OreAssemblerRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, INPUT_Y).addItemStack(recipe.ore());
    }

    @Override
    public void draw(OreAssemblerRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        guiGraphics.drawString(font, Component.literal(recipe.yieldPerTick() + " /tick"),
                TEXT_X, TEXT_Y, 0xFFFFFF, false);
        guiGraphics.drawString(font, Component.literal("Cycle: " + seconds(recipe.cycleTicks()) + " s"),
                TEXT_X, TEXT_Y + 9, 0xFFD9A35F, false);
        guiGraphics.drawString(font, Component.literal("Total: " + fe(recipe.totalFe()) + " FE"),
                TEXT_X, TEXT_Y + 18, 0xFFFFFF, false);
    }

    private static String seconds(int ticks) {
        double s = ticks / 20.0;
        return s == Math.floor(s) ? String.valueOf((int) s) : String.format("%.1f", s);
    }

    private static String fe(long value) {
        if (value >= 1_000_000_000L) return String.format("%.2fG", value / 1_000_000_000.0);
        if (value >= 1_000_000L) return String.format("%.0fM", value / 1_000_000.0);
        if (value >= 10_000L) return String.format("%.0fk", value / 1000.0);
        return String.valueOf(value);
    }
}