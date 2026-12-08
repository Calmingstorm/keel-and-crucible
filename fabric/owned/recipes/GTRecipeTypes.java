package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeType;

import java.util.Map;

/** Native recipe types whose payloads and serializers are available on Fabric. */
public final class GTRecipeTypes {

    public static final String ELECTRIC = "electric";
    private static final String COMPRESSOR = "compressor";

    // Native setMaxIOSize(1, 1, 0, 0), setEUIO(IN), and prepareBuilder(duration(200).EUt(2)).
    public static final FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> COMPRESSOR_RECIPES =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_TYPE, COMPRESSOR,
                    () -> new GTRecipeType(FabricRegistryBootstrap.id(COMPRESSOR), ELECTRIC,
                            GTRecipeSerializers.COMPRESSOR.get(),
                            Map.of(FabricRecipeRegistries.ITEM.get(), 1, FabricRecipeRegistries.EU.get(), 1),
                            Map.of(FabricRecipeRegistries.ITEM.get(), 1), 200, new EnergyStack(2),
                            GTSoundEntries.COMPRESSOR.holder()));

    static {
        // Bind the exact default category owned by the type; never manufacture a parallel codec-only category.
        FabricRegistryBootstrap.REGISTRATIONS.defer(FabricRecipeRegistries.RECIPE_CATEGORIES, COMPRESSOR,
                () -> COMPRESSOR_RECIPES.get().getCategory());
    }

    private GTRecipeTypes() {}

    /** Declare after the sound, capability and serializer entries, before the registration plan is sealed. */
    public static void init() {}
}
