package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.recipe.StrictShapedRecipe;

import com.mojang.serialization.DataResult;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class GTRecipeSerializers {

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister
            .create(Registries.RECIPE_SERIALIZER, GTCEu.MOD_ID);

    // ShapedRecipe#getSerializer is narrowed to RecipeSerializer<ShapedRecipe> in 26.3.
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ShapedRecipe>> CRAFTING_SHAPED_STRICT =
            SERIALIZERS.register("crafting_shaped_strict",
                    () -> new RecipeSerializer<>(StrictShapedRecipe.MAP_CODEC.flatXmap(DataResult::success,
                            recipe -> recipe instanceof StrictShapedRecipe strict ? DataResult.success(strict)
                                    : DataResult.error(() -> "Expected a strict shaped recipe")),
                            StrictShapedRecipe.STREAM_CODEC.map(recipe -> recipe, StrictShapedRecipe.class::cast)));

    private GTRecipeSerializers() {}

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }
}
