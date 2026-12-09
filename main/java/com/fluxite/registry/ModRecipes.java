package com.fluxite.registry;

import com.fluxite.recipe.AssemblingRecipe;
import com.fluxite.recipe.AdvancedDysonModuleRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRecipes {

    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, "fluxite");
    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, "fluxite");

    public static final DeferredHolder<RecipeType<?>, RecipeType<AssemblingRecipe>> ASSEMBLING_TYPE =
            RECIPE_TYPES.register("assembling", () -> new RecipeType<AssemblingRecipe>() {
                @Override
                public String toString() {
                    return "fluxite:assembling";
                }
            });

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AssemblingRecipe>> ASSEMBLING_SERIALIZER =
            RECIPE_SERIALIZERS.register("assembling", () -> AssemblingRecipe.SERIALIZER);

    /** Crafting-table recipe for the advanced Dyson Laser Control Module. Its whole layout and
     *  its NBT-carrying result are implemented in code, so the JSON only names it. */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AdvancedDysonModuleRecipe>> ADVANCED_DYSON_MODULE_SERIALIZER =
            RECIPE_SERIALIZERS.register("advanced_dyson_module", () -> AdvancedDysonModuleRecipe.SERIALIZER);

    public static void register(IEventBus modBus) {
        RECIPE_TYPES.register(modBus);
        RECIPE_SERIALIZERS.register(modBus);
    }

    private ModRecipes() {}
}
