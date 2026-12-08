package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.ShapedFluidContainerRecipe;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidContainerIngredient;

import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class GTRecipeSerializers {

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister
            .create(Registries.RECIPE_SERIALIZER, GTCEu.MOD_ID);
    private static final DeferredRegister<IngredientType<?>> INGREDIENTS = DeferredRegister
            .create(NeoForgeRegistries.Keys.INGREDIENT_TYPES, GTCEu.MOD_ID);

    public static final DeferredHolder<IngredientType<?>, IngredientType<FluidContainerIngredient>> FLUID_CONTAINER =
            INGREDIENTS.register("fluid_container", () -> new IngredientType<>(FluidContainerIngredient.MAP_CODEC,
                    FluidContainerIngredient.STREAM_CODEC));

    // ShapedRecipe#getSerializer is narrowed to RecipeSerializer<ShapedRecipe> in 26.3.
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ShapedRecipe>> CRAFTING_SHAPED_STRICT =
            SERIALIZERS.register("crafting_shaped_strict",
                    () -> new RecipeSerializer<>(StrictShapedRecipe.MAP_CODEC.flatXmap(DataResult::success,
                            recipe -> recipe instanceof StrictShapedRecipe strict ? DataResult.success(strict)
                                    : DataResult.error(() -> "Expected a strict shaped recipe")),
                            StrictShapedRecipe.STREAM_CODEC.map(recipe -> recipe, StrictShapedRecipe.class::cast)));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ShapedRecipe>> CRAFTING_SHAPED_FLUID_CONTAINER =
            SERIALIZERS.register("crafting_shaped_fluid_container", () -> new RecipeSerializer<>(
                    ShapedFluidContainerRecipe.MAP_CODEC.flatXmap(DataResult::success,
                            recipe -> recipe instanceof ShapedFluidContainerRecipe fluid ? DataResult.success(fluid)
                                    : DataResult.error(() -> "Expected a shaped fluid container recipe")),
                    ShapedFluidContainerRecipe.STREAM_CODEC.map(recipe -> recipe, ShapedFluidContainerRecipe.class::cast)));

    private GTRecipeSerializers() {}

    public static void register(IEventBus bus) {
        INGREDIENTS.register(bus);
        SERIALIZERS.register(bus);
    }
}
