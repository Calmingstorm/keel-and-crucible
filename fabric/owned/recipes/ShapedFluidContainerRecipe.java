// Fabric adaptation of the native shaped fluid-container recipe. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;
import com.gregtechceu.gtceu.common.data.GTRecipeSerializers;

import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public class ShapedFluidContainerRecipe extends ShapedRecipe {

    private final ShapedRecipePattern pattern;
    private final ItemStack result;

    public ShapedFluidContainerRecipe(String group, CraftingBookCategory category,
                                      ShapedRecipePattern pattern, ItemStack result, boolean showNotification) {
        super(group, category, pattern, result, showNotification);
        this.pattern = pattern;
        this.result = result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = super.getRemainingItems(input);
        if (input.width() != this.getWidth() || input.height() != this.getHeight()) return remaining;
        // CraftingInput is already trimmed. Use vanilla's mirrored-first precedence and require
        // a complete match so an unrelated, compatible container cannot supply the remainder.
        if (!replaceFluidRemainders(input, remaining, true)) {
            replaceFluidRemainders(input, remaining, false);
        }
        return remaining;
    }

    private boolean replaceFluidRemainders(CraftingInput input, NonNullList<ItemStack> remaining, boolean mirrored) {
        var drained = new ItemStack[input.size()];
        for (int y = 0; y < this.getHeight(); y++) {
            for (int x = 0; x < this.getWidth(); x++) {
                int row = y * this.getWidth();
                int slot = row + x;
                var ingredient = this.getIngredients().get(row + (mirrored ? this.getWidth() - 1 - x : x));
                var stack = input.getItem(slot);
                if (ingredient.getCustomIngredient() instanceof FluidContainerIngredient fluid) {
                    drained[slot] = fluid.getExtractedStack(stack);
                    if (drained[slot] == null) return false;
                } else if (!ingredient.test(stack)) {
                    return false;
                }
            }
        }
        for (int slot = 0; slot < drained.length; slot++) {
            if (drained[slot] != null) remaining.set(slot, drained[slot]);
        }
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return GTRecipeSerializers.CRAFTING_SHAPED_FLUID_CONTAINER.get();
    }

    public static class Serializer implements RecipeSerializer<ShapedFluidContainerRecipe> {

        public static final MapCodec<ShapedFluidContainerRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.result),
                Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
        ).apply(instance, ShapedFluidContainerRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ShapedFluidContainerRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> {
                    buffer.writeUtf(recipe.getGroup());
                    buffer.writeEnum(recipe.category());
                    ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
                    ItemStack.STREAM_CODEC.encode(buffer, recipe.result);
                    buffer.writeBoolean(recipe.showNotification());
                },
                buffer -> new ShapedFluidContainerRecipe(buffer.readUtf(), buffer.readEnum(CraftingBookCategory.class),
                        ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer),
                        buffer.readBoolean()));

        @Override
        public MapCodec<ShapedFluidContainerRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ShapedFluidContainerRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
