package com.gregtechceu.gtceu.common.data;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.sound.SoundEntry;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistrations;
import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;

import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Native recipe types whose payloads and serializers are available on Fabric. */
public final class GTRecipeTypes {

    public static final String ELECTRIC = "electric";
    // Native declaration order within this subset. Slot counts are item-in/out, then fluid-in/out.
    public static final FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> MACERATOR_RECIPES =
            electric("macerator", 1, 4, 0, 0, 150, 2, GTSoundEntries.MACERATOR::holder);
    public static final FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> COMPRESSOR_RECIPES =
            electric("compressor", GTRecipeSerializers.COMPRESSOR, 1, 1, 0, 0, 200, 2, GTSoundEntries.COMPRESSOR::holder);
    public static final FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> EXTRACTOR_RECIPES =
            electric("extractor", 1, 1, 0, 1, 400, 2, () -> null);

    public static final FabricRegistrations.Entry<GTRecipeCategory, GTRecipeCategory> MACERATOR_RECYCLING =
            FabricRegistryBootstrap.REGISTRATIONS.defer(FabricRecipeRegistries.RECIPE_CATEGORIES, "macerator_recycling",
                    () -> GTRecipeCategory.create(FabricRegistryBootstrap.id("macerator_recycling"), MACERATOR_RECIPES.get()));

    private static FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> electric(String path, int itemIn, int itemOut,
            int fluidIn, int fluidOut, int duration, int eut, Supplier<@Nullable Holder<SoundEntry>> sound) {
        var serializer = FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_SERIALIZER,
                path, GTRecipeSerializer::new);
        return electric(path, serializer, itemIn, itemOut, fluidIn, fluidOut, duration, eut, sound);
    }

    private static FabricRegistrations.Entry<RecipeType<?>, GTRecipeType> electric(String path,
            FabricRegistrations.Entry<RecipeSerializer<?>, GTRecipeSerializer> serializer, int itemIn, int itemOut,
            int fluidIn, int fluidOut, int duration, int eut, Supplier<@Nullable Holder<SoundEntry>> sound) {
        var entry = FabricRegistryBootstrap.REGISTRATIONS.defer(BuiltInRegistries.RECIPE_TYPE, path,
                () -> new GTRecipeType(FabricRegistryBootstrap.id(path), ELECTRIC, serializer.get(),
                        slots(itemIn, fluidIn, true), slots(itemOut, fluidOut, false), duration, new EnergyStack(eut),
                        sound.get()));
        // Bind the exact default category owned by the type.
        FabricRegistryBootstrap.REGISTRATIONS.defer(FabricRecipeRegistries.RECIPE_CATEGORIES, path,
                () -> entry.get().getCategory());
        return entry;
    }

    private static Map<RecipeCapability<?>, Integer> slots(int items, int fluids, boolean energy) {
        Map<RecipeCapability<?>, Integer> slots = new LinkedHashMap<>();
        if (items > 0) slots.put(FabricRecipeRegistries.ITEM.get(), items);
        if (fluids > 0) slots.put(FabricRecipeRegistries.FLUID.get(), fluids);
        if (energy) slots.put(FabricRecipeRegistries.EU.get(), 1);
        return slots;
    }

    private GTRecipeTypes() {}

    /** Declare after the sound, capability and serializer entries, before the registration plan is sealed. */
    public static void init() {}
}
