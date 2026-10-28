package com.fluxite.compat.jei;

import com.mojang.logging.LogUtils;
import com.fluxite.FluxiteMod;
import com.fluxite.recipe.AssemblingRecipe;
import com.fluxite.registry.ModItems;
import com.fluxite.registry.ModRecipes;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.data.OreYield;
import net.minecraft.world.item.BlockItem;
import java.util.ArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.List;

/** Discovered by JEI's @JeiPlugin scan, so this class is only loaded when JEI itself is running -
 *  safe for players without it (the JEI API is compileOnly in build.gradle). */
@JeiPlugin
public class FluxiteJeiPlugin implements IModPlugin {

    private static final ResourceLocation PLUGIN_ID = ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_ID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new AssemblingRecipeCategory(guiHelper),
                new GeneratorFuelCategory(guiHelper),
                new OreAssemblerRecipeCategory(guiHelper));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            // JEI can initialise before a world exists. Nothing here can be priced without one,
            // and this early return is the single most likely reason a category silently has
            // no recipes and therefore never appears at all.
            com.mojang.logging.LogUtils.getLogger().warn(
                    "[Fluxite] JEI registered with no client level; ore page will be empty");
            return;
        }
        List<RecipeHolder<AssemblingRecipe>> recipes =
                mc.level.getRecipeManager().getAllRecipesFor(ModRecipes.ASSEMBLING_TYPE.get());
        registration.addRecipes(AssemblingRecipeCategory.RECIPE_TYPE, recipes.stream().map(RecipeHolder::value).toList());

        // Generator fuels = every item with a furnace burn time (NeoForge extension API), which
        // is exactly the set the machine accepts - not the deprecated vanilla getFuel() map.
        List<GeneratorFuelRecipe> fuels = BuiltInRegistries.ITEM.stream()
                .map(item -> new ItemStack(item))
                .filter(stack -> stack.getBurnTime(RecipeType.SMELTING) > 0)
                .map(stack -> new GeneratorFuelRecipe(stack, stack.getBurnTime(RecipeType.SMELTING)))
                .toList();
        registration.addRecipes(GeneratorFuelCategory.RECIPE_TYPE, fuels);

var oreRecipes = buildOreRecipes(mc.level);
        // This line is the one that says WHICH half of the dedicated-server problem it is: a
        // false here means the price packet never landed before JEI built its list.
        com.mojang.logging.LogUtils.getLogger().info(
                "[Fluxite] JEI registering " + oreRecipes.size() + " ore recipes (synced prices: "
                        + com.fluxite.data.OreYield.hasSyncedPrices() + ")");
        registration.addRecipes(OreAssemblerRecipeCategory.RECIPE_TYPE, oreRecipes);
    }

    /**
     * Walks {@code c:ores} and prices everything the machine can actually grow.
     *
     * <p>Priced from the live placed-feature and biome registries, so this matches the machine
     * exactly, including modpack ore overrides. Ores that generate nowhere resolve to zero yield
     * and are dropped rather than listed with a price they cannot meet.
     */
    public static List<OreAssemblerRecipe> buildOreRecipes(net.minecraft.world.level.Level level) {
        List<OreAssemblerRecipe> out = new ArrayList<>();
        try {
            var tag = BuiltInRegistries.ITEM.getTag(OreYield.ORES);
            if (tag.isEmpty()) return out;

            var access = level.registryAccess();
            for (var holder : tag.get()) {
                if (!(holder.value() instanceof BlockItem blockItem)) continue;
                try {
                    OreYield.Info info = OreYield.of(access, blockItem.getBlock());
                    OreAssemblerRecipe entry =
                            OreAssemblerRecipe.of(new ItemStack(holder.value()), info);
                    if (entry != null) out.add(entry);
                } catch (RuntimeException e) {
                    // One unpriceable ore is skipped rather than taking the page - and with it
                    // every other Fluxite category - down with it.
                    com.mojang.logging.LogUtils.getLogger().warn(
                            "[Fluxite] skipping ore {}: could not be priced",
                            holder.value().builtInRegistryHolder().key().location(), e);
                }
            }
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Fluxite: could not build the ore assembler JEI page", e);
            return List.of();
        }
// Cheapest first - the common ores are what people are looking for.
        out.sort(java.util.Comparator.comparingLong(OreAssemblerRecipe::fePerOre));

        // The growing blocks are not in c:ores - they are not ores, they are seeds - so the tag`r`n        // walk above never sees them. They belong on the same page though, priced exactly as the`r`n        // machine runs them: against nether quartz.
        try {
            OreYield.Info quartz = OreYield.of(level.registryAccess(),
                    com.fluxite.block.OreAssemblerGrowth.priceReference());
            if (quartz.valid()) {
                for (var shatter : com.fluxite.block.OreAssemblerGrowth.all()) {
                    OreAssemblerRecipe entry = OreAssemblerRecipe.grown(shatter, quartz);
                    if (entry != null) out.add(entry);
                }
            }
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().warn(
                    "[Fluxite] could not price the growing inputs", e);
        }
        out.sort(java.util.Comparator.comparingLong(OreAssemblerRecipe::fePerOre));
        return out;
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(ModItems.FLUXITE_ASSEMBLER.get()), AssemblingRecipeCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModItems.GENERATOR.get()), GeneratorFuelCategory.RECIPE_TYPE);
        registration.addRecipeCatalyst(new ItemStack(ModItems.ORE_ASSEMBLER.get()), OreAssemblerRecipeCategory.RECIPE_TYPE);
    }
}
