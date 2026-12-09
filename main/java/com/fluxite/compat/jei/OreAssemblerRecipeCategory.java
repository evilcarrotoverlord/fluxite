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
    private static final int OUTPUT_X = 54;
    private static final int OUTPUT_Y = 6;
    private static final int TEXT_X = 6;
    private static final int TEXT_Y = 28;

    private final IDrawable background;
    private final IDrawable icon;

    public OreAssemblerRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(140, 66);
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
        // Production, not usage: an ingredient goes in, something comes out, and the energy to
        // do it is spelled out underneath. For an ore the two are the same block - the seed is
        // never consumed, a completed bar yields one more of the same thing. For the crushables
        // they are genuinely different items in a stack of four, which is why the output slot
        // reads recipe.result() rather than the input.
        builder.addSlot(RecipeIngredientRole.INPUT, INPUT_X, INPUT_Y).addItemStack(recipe.ore());
        builder.addSlot(RecipeIngredientRole.OUTPUT, OUTPUT_X, OUTPUT_Y)
                .addItemStack(recipe.result());
    }

    @Override
    public void draw(OreAssemblerRecipe recipe, IRecipeSlotsView recipeSlotsView, GuiGraphics guiGraphics,
                     double mouseX, double mouseY) {
Font font = Minecraft.getInstance().font;
        // The RESULT's name, not the input's: on a crushable the two are different items, and
        // labelling the row "Glowstone" above a picture of glowstone dust would be a lie.
        // Hover name rather than a raw translation key, so it respects the pack's language and
        // any renaming mods.
        guiGraphics.drawString(font, recipe.result().getHoverName(),
                TEXT_X, TEXT_Y, 0xFFFFFFFF, true);
        // Power per ore leads the stats, because that is the figure you actually compare ores by:
        // a cycle total looks like a different number for no visible reason, and one cycle grows
        // exactly one block, so it is the same cost wearing a misleading label.
        guiGraphics.drawString(font, Component.literal(fe(recipe.fePerOre()) + " FE / ore"),
                TEXT_X, TEXT_Y + 12, 0xFFD9A35F, false);
        guiGraphics.drawString(font, Component.literal("Growth: " + recipe.yieldPerTick() + " /tick"),
                TEXT_X, TEXT_Y + 23, 0xFFAAAAAA, false);
        guiGraphics.drawString(font, Component.literal("Cycle: " + seconds(recipe.cycleTicks()) + " s"),
                TEXT_X, TEXT_Y + 34, 0xFFAAAAAA, false);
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