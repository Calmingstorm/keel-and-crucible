package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.registry.GTRegistries;

import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class GTRecipeCapabilities {

    public static final DeferredHolder<RecipeCapability<?>, ItemRecipeCapability> ITEM = holder(ItemRecipeCapability.CAP);
    public static final DeferredHolder<RecipeCapability<?>, FluidRecipeCapability> FLUID = holder(FluidRecipeCapability.CAP);
    public static final DeferredHolder<RecipeCapability<?>, EURecipeCapability> EU = holder(EURecipeCapability.CAP);

    private GTRecipeCapabilities() {}

    private static <T extends RecipeCapability<?>> DeferredHolder<RecipeCapability<?>, T> holder(T capability) {
        return DeferredHolder.create(GTRegistries.Keys.RECIPE_CAPABILITY, capability.id);
    }

    public static void register(RegisterEvent event) {
        event.register(GTRegistries.Keys.RECIPE_CAPABILITY, helper -> {
            helper.register(ITEM.getId(), ItemRecipeCapability.CAP);
            helper.register(FLUID.getId(), FluidRecipeCapability.CAP);
            helper.register(EU.getId(), EURecipeCapability.CAP);
        });
    }
}
