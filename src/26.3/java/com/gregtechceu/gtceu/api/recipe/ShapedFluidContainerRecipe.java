package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/** Native shaped matching and assembly, with exact drains at fluid-bearing slots. */
public final class ShapedFluidContainerRecipe extends ShapedRecipe {

    public static final MapCodec<ShapedFluidContainerRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            CommonInfo.MAP_CODEC.forGetter(recipe -> recipe.commonInfo),
            CraftingBookInfo.MAP_CODEC.forGetter(recipe -> recipe.bookInfo),
            StrictShapedRecipe.PATTERN_CODEC.forGetter(recipe -> recipe.pattern),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(recipe -> recipe.result))
            .apply(instance, ShapedFluidContainerRecipe::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, ShapedFluidContainerRecipe> STREAM_CODEC = StreamCodec.composite(
            CommonInfo.STREAM_CODEC, recipe -> recipe.commonInfo,
            CraftingBookInfo.STREAM_CODEC, recipe -> recipe.bookInfo,
            ShapedRecipePattern.STREAM_CODEC, recipe -> recipe.pattern,
            ItemStackTemplate.STREAM_CODEC, recipe -> recipe.result,
            ShapedFluidContainerRecipe::new);

    private final ItemStackTemplate result;

    public ShapedFluidContainerRecipe(CommonInfo commonInfo, CraftingBookInfo bookInfo, ShapedRecipePattern pattern,
                                      ItemStackTemplate result) {
        super(commonInfo, bookInfo, pattern, result);
        this.result = result;
    }

    @Override
    public RecipeSerializer<ShapedRecipe> getSerializer() {
        return GTRecipeSerializers.CRAFTING_SHAPED_FLUID_CONTAINER.get();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        if (input.width() == pattern.width() && input.height() == pattern.height()) {
            // Native ShapedRecipePattern tries the mirrored layout first. Match the whole layout, not just a fluid slot.
            var mirrored = remainders(input, true);
            if (mirrored != null) return mirrored;
            var declared = remainders(input, false);
            if (declared != null) return declared;
        }
        return super.getRemainingItems(input);
    }

    private NonNullList<ItemStack> remainders(CraftingInput input, boolean mirrored) {
        var result = super.getRemainingItems(input);
        int width = input.width();
        for (int i = 0; i < input.size(); i++) {
            int patternSlot = mirrored ? i / width * width + (width - 1 - i % width) : i;
            var ingredient = pattern.ingredients().get(patternSlot);
            ItemStack stack = input.getItem(i);
            if (ingredient.isPresent() && ingredient.get().getCustomIngredient() instanceof FluidContainerIngredient fluid) {
                var drained = fluid.drainedRemainder(stack);
                if (drained.isEmpty()) return null;
                result.set(i, drained.get());
            } else if (!Ingredient.testOptionalIngredient(ingredient, stack)) {
                return null;
            }
        }
        return result;
    }
}
