package com.gregtechceu.gtceu.api.capability.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.SerializerIngredient;

import net.neoforged.neoforge.common.crafting.SizedIngredient;

public final class ItemRecipeCapability extends RecipeCapability<SizedIngredient> {

    public static final ItemRecipeCapability CAP = new ItemRecipeCapability();

    private ItemRecipeCapability() {
        super(GTCEu.id("item"), 0xFFD96106, true, 0, SerializerIngredient.INSTANCE);
    }

    @Override
    public SizedIngredient copyInner(SizedIngredient content) {
        return content;
    }

    @Override
    public SizedIngredient copyWithModifier(SizedIngredient content, ContentModifier modifier) {
        return new SizedIngredient(content.ingredient(), Math.max(1, modifier.apply(content.count())));
    }
}
