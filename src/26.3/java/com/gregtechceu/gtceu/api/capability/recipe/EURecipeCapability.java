package com.gregtechceu.gtceu.api.capability.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.content.SerializerEnergyStack;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;

public final class EURecipeCapability extends RecipeCapability<EnergyStack> {

    public static final EURecipeCapability CAP = new EURecipeCapability();

    private EURecipeCapability() {
        super(GTCEu.id("eu"), 0xFFFFFF00, false, 2, SerializerEnergyStack.INSTANCE);
    }

    @Override
    public EnergyStack copyInner(EnergyStack content) {
        return content;
    }

    @Override
    public EnergyStack copyWithModifier(EnergyStack content, ContentModifier modifier) {
        return content.withVoltage(modifier.apply(content.voltage()));
    }
}
