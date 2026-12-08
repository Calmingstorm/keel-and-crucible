package com.gregtechceu.gtceu.api.capability.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.SerializerFluidIngredient;

import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

public final class FluidRecipeCapability extends RecipeCapability<SizedFluidIngredient> {

    public static final FluidRecipeCapability CAP = new FluidRecipeCapability();

    private FluidRecipeCapability() {
        super(GTCEu.id("fluid"), 0xFF3C70EE, true, 1, SerializerFluidIngredient.INSTANCE);
    }

    @Override
    public SizedFluidIngredient copyInner(SizedFluidIngredient content) {
        return content;
    }

    @Override
    public SizedFluidIngredient copyWithModifier(SizedFluidIngredient content, ContentModifier modifier) {
        return new SizedFluidIngredient(content.ingredient(), Math.max(1, modifier.apply(content.amount())));
    }
}
