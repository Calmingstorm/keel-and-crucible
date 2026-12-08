package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.condition.RecipeConditionType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.common.recipe.condition.RainingCondition;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class GTRecipeConditions {

    public static final DeferredHolder<RecipeConditionType<?>, RecipeConditionType<RainingCondition>> RAINING =
            DeferredHolder.create(GTRegistries.Keys.RECIPE_CONDITION, GTCEu.id("rain"));

    private GTRecipeConditions() {}

    public static void register(RegisterEvent event) {
        event.register(GTRegistries.Keys.RECIPE_CONDITION, RAINING.getId(),
                () -> new RecipeConditionType<>(RainingCondition::new, RainingCondition.CODEC));
    }
}
