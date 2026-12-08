package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The native machine recipe type. Machine execution and viewer layout attach separately. */
public final class GTRecipeType implements RecipeType<GTRecipe> {

    public final Identifier id;
    private final GTRecipeCategory category;
    private final RecipeSerializer<GTRecipe> serializer;
    private final Map<String, Map<Identifier, GTRecipe>> researchEntries = new HashMap<>();

    public GTRecipeType(Identifier id) {
        this.id = Objects.requireNonNull(id);
        this.category = GTRecipeCategory.createDefault(this);
        this.serializer = GTRecipeSerializer.forType(this);
    }

    public GTRecipeCategory getCategory() {
        return category;
    }

    public RecipeSerializer<GTRecipe> getSerializer() {
        return serializer;
    }

    public Component getName() {
        return category.getName();
    }

    /** Only explicit callers populate the index; disk and stream decoding leave it alone. */
    public void addDataStickEntry(String researchId, GTRecipe recipe) {
        if (recipe.getType() != this) throw new IllegalArgumentException("Recipe is not a " + id + " recipe");
        Identifier recipeId = Objects.requireNonNull(recipe.getId(), "Bind the recipe holder ID first");
        researchEntries.computeIfAbsent(researchId, key -> new LinkedHashMap<>()).put(recipeId, recipe);
    }

    public @Nullable Collection<GTRecipe> getDataStickEntry(String researchId) {
        var entries = researchEntries.get(researchId);
        return entries == null ? null : List.copyOf(entries.values());
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
