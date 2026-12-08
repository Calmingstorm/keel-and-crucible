package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

public final class GTRecipeTypes {

    public static final GTRecipeType COMPRESSOR_RECIPES = new GTRecipeType(GTCEu.id("compressor"));
    public static final GTRecipeType EXTRACTOR_RECIPES = new GTRecipeType(GTCEu.id("extractor"));
    public static final GTRecipeType MACERATOR_RECIPES = new GTRecipeType(GTCEu.id("macerator"));
    public static final GTRecipeCategory MACERATOR_RECYCLING =
            new GTRecipeCategory(GTCEu.id("macerator_recycling"), () -> MACERATOR_RECIPES);
    public static final GTRecipeCategory EXTRACTOR_RECYCLING =
            new GTRecipeCategory(GTCEu.id("extractor_recycling"), () -> EXTRACTOR_RECIPES);
    private static final List<GTRecipeType> TYPES = List.of(COMPRESSOR_RECIPES, EXTRACTOR_RECIPES, MACERATOR_RECIPES);

    private GTRecipeTypes() {}

    public static void register(RegisterEvent event) {
        event.register(GTRegistries.Keys.RECIPE_CATEGORY, helper -> {
            TYPES.forEach(type -> helper.register(type.id, type.getCategory()));
            helper.register(MACERATOR_RECYCLING.id, MACERATOR_RECYCLING);
            helper.register(EXTRACTOR_RECYCLING.id, EXTRACTOR_RECYCLING);
        });
        event.register(Registries.RECIPE_TYPE,
                helper -> TYPES.forEach(type -> helper.register(type.id, type)));
        event.register(Registries.RECIPE_SERIALIZER,
                helper -> TYPES.forEach(type -> helper.register(type.id, type.getSerializer())));
    }
}
