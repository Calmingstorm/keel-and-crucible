package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType.ItemFluidLimits;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.List;

public final class GTRecipeTypes {

    public static final GTRecipeType COMPRESSOR_RECIPES = new GTRecipeType(GTCEu.id("compressor"), new ItemFluidLimits(1, 1, 0, 0));
    public static final GTRecipeType ELECTROLYZER_RECIPES = new GTRecipeType(GTCEu.id("electrolyzer"), new ItemFluidLimits(2, 6, 1, 6));
    public static final GTRecipeType EXTRACTOR_RECIPES = new GTRecipeType(GTCEu.id("extractor"), new ItemFluidLimits(1, 1, 0, 1));
    private static final List<GTRecipeType> TYPES = List.of(COMPRESSOR_RECIPES, ELECTROLYZER_RECIPES, EXTRACTOR_RECIPES);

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
