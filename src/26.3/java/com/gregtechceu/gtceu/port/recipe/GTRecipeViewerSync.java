package com.gregtechceu.gtceu.port.recipe;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;

import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

import java.util.List;

@EventBusSubscriber(modid = GTCEu.MOD_ID)
final class GTRecipeViewerSync {

    // Deliberately not all registered recipe types (nor a namespace filter on recipe IDs).
    static final List<RecipeType<?>> TYPES = List.of(GTRecipeTypes.COMPRESSOR_RECIPES, GTRecipeTypes.ELECTROLYZER_RECIPES,
            GTRecipeTypes.EXTRACTOR_RECIPES);

    @SubscribeEvent
    static void sync(OnDatapackSyncEvent event) {
        event.sendRecipes(TYPES);
    }
}
