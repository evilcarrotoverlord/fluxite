package com.fluxite.recipe;

import com.fluxite.data.AbilityModuleData;
import com.fluxite.registry.ModDataComponents;
import com.fluxite.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Upgrades an ordinary Dyson Laser Control Module into the advanced one:
 * <pre>
 *     .  W  .
 *     I  D  I
 *     .  I  .
 * </pre>
 * with {@code W} the warp module, {@code D} the Dyson Laser Control Module and {@code I} an
 * infused plate.
 *
 * <p>Extends {@link ShapedRecipe} rather than implementing {@code Recipe} directly, which is not a
 * style preference. Anything a crafting-table recipe must be, JEI assumes it is:
 * {@code VanillaRecipes#getCraftingRecipes} walks every recipe of type {@code CRAFTING} and casts it
 * to {@code CraftingRecipe} without checking. A hand-rolled recipe that reports the CRAFTING type
 * therefore passes JEI's filter and then throws {@code ClassCastException} on the cast, which
 * surfaces as an immediate disconnect on the {@code update_recipes} packet. Being a real
 * {@code CraftingRecipe} also means the recipe book, the crafting grid highlighting and shift-click
 * all work with no extra code.
 *
 * <p>The only behaviour added is the result: vanilla shaped recipes always emit a pristine stack,
 * so a module carrying power upgrades or a fire mode would silently lose both on upgrade - exactly
 * the data a player most wants to keep. {@link #assemble} copies the source module's
 * {@link AbilityModuleData} component onto the result, deep-copying each stack so the result does
 * not alias the input's list. */
public class AdvancedDysonModuleRecipe extends ShapedRecipe {

    public AdvancedDysonModuleRecipe(String group, CraftingBookCategory category,
                                     ShapedRecipePattern pattern, ItemStack result) {
        super(group, category, pattern, result);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack result = super.assemble(input, registries);

        // Find the module being upgraded anywhere in the grid. Scanning beats hard-coding the
        // centre cell: the shape is matched by vanilla, which permits the recipe to be laid out
        // offset or trimmed the same way every other shaped recipe is.
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (!stack.is(ModItems.DYSON_LASER_CONTROL_MODULE.get())) continue;
            AbilityModuleData data = stack.get(ModDataComponents.ABILITY_MODULE_DATA.get());
            if (data != null) {
                result.set(ModDataComponents.ABILITY_MODULE_DATA.get(),
                        new AbilityModuleData(data.items().stream().map(ItemStack::copy).toList(),
                                data.destructionMode()));
            }
            break;
        }
        return result;
    }

    /** The fixed shape:
     * <pre>
     *     .  W  .
     *     I  D  I
     *     .  I  .
     * </pre>
     *
     * Built in code rather than read from the JSON for the same reason the old hand-rolled recipe
     * was: every one of those nine cells is meaningful, and there is nothing a datapack should be
     * able to reconfigure about which one holds the module being upgraded. Keeping it here also
     * means the serializer needs nothing but vanilla's public codecs - see {@link #CODEC}. */
    private static ShapedRecipePattern buildPattern() {
        return ShapedRecipePattern.of(
                Map.of(
                        'w', Ingredient.of(ModItems.FLUXITE_WARP.get()),
                        'i', Ingredient.of(ModItems.FLUXITE_PLATE_INFUSED.get()),
                        'n', Ingredient.of(ModItems.DYSON_LASER_CONTROL_MODULE.get())),
                List.of(" w ", "ini", " i "));
    }

    private static final ShapedRecipePattern PATTERN = buildPattern();

    private static final MapCodec<AdvancedDysonModuleRecipe> CODEC =
            RecordCodecBuilder.mapCodec(inst -> inst.group(
                    // optionalFieldOf(name, default) - the single-arg overload returns
                    // MapCodec<Optional<A>> and does not fit a RecordCodecBuilder group.
                    // Lambda parameter types are spelled out because javac will not infer the
                    // record's type argument through this chain of chained generics.
                    Codec.STRING.optionalFieldOf("group", "")
                            .forGetter((AdvancedDysonModuleRecipe r) -> r.getGroup()),
                    CraftingBookCategory.CODEC.optionalFieldOf("category", CraftingBookCategory.MISC)
                            .forGetter((AdvancedDysonModuleRecipe r) -> r.category()),
                    ItemStack.CODEC.fieldOf("result")
                            .forGetter((AdvancedDysonModuleRecipe r) -> r.getResultItem(null))
            ).apply(inst, (String group, CraftingBookCategory category, ItemStack result)
                    -> new AdvancedDysonModuleRecipe(group, category, PATTERN, result)));

    // Written out by hand rather than with StreamCodec.composite: the ByteBuf-typed vanilla codecs
    // (ByteBufCodecs.STRING_UTF8, CraftingBookCategory.STREAM_CODEC) are StreamCodec<ByteBuf, T>,
    // which cannot satisfy composite's ? super RegistryFriendlyByteBuf bound alongside
    // ItemStack.STREAM_CODEC. Encoding a RegistryFriendlyByteBuf through a ByteBuf codec is fine -
    // it is a subtype - so this just spells the sequence out.
    private static final StreamCodec<RegistryFriendlyByteBuf, AdvancedDysonModuleRecipe> STREAM_CODEC =
            StreamCodec.of(
                    (buf, recipe) -> {
                        ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8)
                                .encode(buf, Optional.ofNullable(recipe.getGroup()));
                        CraftingBookCategory.STREAM_CODEC.encode(buf, recipe.category());
                        ItemStack.STREAM_CODEC.encode(buf, recipe.getResultItem(null));
                    },
                    buf -> new AdvancedDysonModuleRecipe(
                            ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8)
                                    .decode(buf).orElse(null),
                            CraftingBookCategory.STREAM_CODEC.decode(buf),
                            PATTERN,
                            ItemStack.STREAM_CODEC.decode(buf)));

    public static final RecipeSerializer<AdvancedDysonModuleRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public MapCodec<AdvancedDysonModuleRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AdvancedDysonModuleRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    };
}
