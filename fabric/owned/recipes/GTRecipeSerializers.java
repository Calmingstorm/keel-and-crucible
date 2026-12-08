// Fabric registration of the supported native serializers. LGPL-3.0; see LICENSE.
package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.ShapedEnergyTransferRecipe;
import com.gregtechceu.gtceu.api.recipe.ShapedFluidContainerRecipe;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;

public final class GTRecipeSerializers {

    public static final FabricRegistrations.Entry<RecipeSerializer<?>, StrictShapedRecipe.Serializer> CRAFTING_SHAPED_STRICT =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_SERIALIZER,
                    "crafting_shaped_strict", StrictShapedRecipe.Serializer::new);
    public static final FabricRegistrations.Entry<RecipeSerializer<?>, ShapedEnergyTransferRecipe.Serializer> CRAFTING_SHAPED_ENERGY_TRANSFER =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_SERIALIZER,
                    "crafting_shaped_energy_transfer", ShapedEnergyTransferRecipe.Serializer::new);
    public static final FabricRegistrations.Entry<RecipeSerializer<?>, ShapedFluidContainerRecipe.Serializer> CRAFTING_SHAPED_FLUID_CONTAINER =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_SERIALIZER,
                    "crafting_shaped_fluid_container", ShapedFluidContainerRecipe.Serializer::new);
    public static final FabricRegistrations.Entry<RecipeSerializer<?>, GTRecipeSerializer> COMPRESSOR =
            FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_SERIALIZER,
                    "compressor", GTRecipeSerializer::new);

    private GTRecipeSerializers() {}

    public static void init() {
        ChanceLogic.init();
    }
}
