package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.Level;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** Vanilla shaped placement and assembly, but only in the declared orientation. */
public final class StrictShapedRecipe extends ShapedRecipe {

    private static final MapCodec<ShapedRecipePattern> PATTERN_CODEC = MapCodec.of(
            ShapedRecipePattern.MAP_CODEC,
            ShapedRecipePattern.Data.MAP_CODEC.flatMap(data -> {
                // 26.3's native unpacker indexes the first row after trimming; an all-space
                // pattern has no such row. Reject it through the codec instead of throwing.
                if (data.pattern().stream().allMatch(row -> row.chars().allMatch(ch -> ch == ' '))) {
                    return DataResult.error(() -> "Invalid pattern: no ingredients");
                }
                try {
                    return DataResult.success(ShapedRecipePattern.of(data.key(), data.pattern()));
                } catch (IllegalStateException e) {
                    return DataResult.error(e::getMessage);
                }
            }));

    public static final MapCodec<StrictShapedRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            PATTERN_CODEC.forGetter(recipe -> recipe.pattern),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(recipe -> recipe.result))
            .apply(instance, StrictShapedRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, StrictShapedRecipe> STREAM_CODEC = StreamCodec.composite(
            CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
            ShapedRecipePattern.STREAM_CODEC, recipe -> recipe.pattern,
            ItemStackTemplate.STREAM_CODEC, recipe -> recipe.result,
            StrictShapedRecipe::new);

    private final ItemStackTemplate result;

    public StrictShapedRecipe(CommonInfo commonInfo, CraftingBookInfo bookInfo, ShapedRecipePattern pattern,
                              ItemStackTemplate result) {
        super(commonInfo, bookInfo, pattern, result);
        this.result = result;
    }

    @Override
    public RecipeSerializer<ShapedRecipe> getSerializer() {
        return GTRecipeSerializers.CRAFTING_SHAPED_STRICT.get();
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        // CraftingInput.of/ofPositioned trim empty outer rows and columns. Comparing these
        // bounds permits translations while rejecting stray stacks outside the recipe.
        if (input.width() != pattern.width() || input.height() != pattern.height()) return false;
        for (int slot = 0; slot < input.size(); slot++) {
            if (!Ingredient.testOptionalIngredient(pattern.ingredients().get(slot), input.getItem(slot))) return false;
        }
        return true;
    }
}
