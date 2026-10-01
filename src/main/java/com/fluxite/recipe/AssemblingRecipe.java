package com.fluxite.recipe;

import com.fluxite.registry.ModRecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/** Shapeless recipe for the Fluxite Assembler: up to 8 ingredients in any arrangement, a
 *  result, and optional energy_cost/processing_ticks defaulting to the block entity's base
 *  values. Matching requires the non-empty input count to equal the ingredient count. */
public record AssemblingRecipe(List<Ingredient> ingredients, ItemStack result,
                                long energyCost, int processingTicks) implements Recipe<AssemblingRecipeInput> {

    @Override
    public boolean matches(AssemblingRecipeInput input, Level level) {
        List<Ingredient> remaining = new ArrayList<>(ingredients);
        int nonEmptyCount = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            nonEmptyCount++;
            boolean matched = false;
            for (int j = 0; j < remaining.size(); j++) {
                if (remaining.get(j).test(stack)) {
                    remaining.remove(j);
                    matched = true;
                    break;
                }
            }
            if (!matched) return false;
        }
        return remaining.isEmpty() && nonEmptyCount == ingredients.size();
    }

    @Override
    public ItemStack assemble(AssemblingRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public RecipeSerializer<AssemblingRecipe> getSerializer() {
        return SERIALIZER;
    }

    @Override
    public RecipeType<AssemblingRecipe> getType() {
        return ModRecipes.ASSEMBLING_TYPE.get();
    }

    public static final RecipeSerializer<AssemblingRecipe> SERIALIZER = new RecipeSerializer<>() {

        private static final MapCodec<AssemblingRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                Ingredient.CODEC.listOf().fieldOf("ingredients").forGetter(AssemblingRecipe::ingredients),
                ItemStack.CODEC.fieldOf("result").forGetter(AssemblingRecipe::result),
                // Defaults reference the block entity's own constants, so a rebalance there
                // can't leave recipes silently using a stale cost/processing time.
                Codec.LONG.optionalFieldOf("energy_cost", com.fluxite.block.FluxiteAssemblerBlockEntity.BASE_ENERGY_PER_CRAFT).forGetter(AssemblingRecipe::energyCost),
                Codec.INT.optionalFieldOf("processing_ticks", com.fluxite.block.FluxiteAssemblerBlockEntity.BASE_PROCESS_TICKS).forGetter(AssemblingRecipe::processingTicks)
        ).apply(inst, AssemblingRecipe::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, AssemblingRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.list()), AssemblingRecipe::ingredients,
                ItemStack.STREAM_CODEC, AssemblingRecipe::result,
                ByteBufCodecs.VAR_LONG, AssemblingRecipe::energyCost,
                ByteBufCodecs.VAR_INT, AssemblingRecipe::processingTicks,
                AssemblingRecipe::new
        );

        @Override
        public MapCodec<AssemblingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AssemblingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    };
}
