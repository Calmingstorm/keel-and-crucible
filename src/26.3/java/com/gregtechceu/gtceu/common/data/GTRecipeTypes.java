package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

public final class GTRecipeTypes {

    public static final GTRecipeType COMPRESSOR_RECIPES = new GTRecipeType(GTCEu.id("compressor"));
    public static final GTRecipeType EXTRACTOR_RECIPES = new GTRecipeType(GTCEu.id("extractor"));
    public static final GTRecipeType STEAM_BOILER_RECIPES = new GTRecipeType(GTCEu.id("steam_boiler"));
    public static final GTRecipeType LARGE_BOILER_RECIPES = new GTRecipeType(GTCEu.id("large_boiler"));
    private static final List<GTRecipeType> TYPES = List.of(COMPRESSOR_RECIPES, EXTRACTOR_RECIPES,
            STEAM_BOILER_RECIPES, LARGE_BOILER_RECIPES);

    private GTRecipeTypes() {}

    public static void register(RegisterEvent event) {
        event.register(GTRegistries.Keys.RECIPE_CATEGORY,
                helper -> TYPES.forEach(type -> helper.register(type.id, type.getCategory())));
        event.register(Registries.RECIPE_TYPE,
                helper -> TYPES.forEach(type -> helper.register(type.id, type)));
        event.register(Registries.RECIPE_SERIALIZER,
                helper -> TYPES.forEach(type -> helper.register(type.id, type.getSerializer())));
    }
}
