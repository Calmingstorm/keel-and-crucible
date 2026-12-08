package com.gregtechceu.gtceu.api.recipe.category;

import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Objects;
import java.util.function.Supplier;

public final class GTRecipeCategory {

    public final Identifier id;
    private final Supplier<GTRecipeType> recipeType;
    private final boolean isDefault;

    public GTRecipeCategory(Identifier id, Supplier<GTRecipeType> recipeType) {
        this(id, recipeType, false);
    }

    private GTRecipeCategory(Identifier id, Supplier<GTRecipeType> recipeType, boolean isDefault) {
        this.id = Objects.requireNonNull(id);
        this.recipeType = Objects.requireNonNull(recipeType);
        this.isDefault = isDefault;
    }

    /** Creation is independent of registry insertion; types and categories have separate events. */
    public static GTRecipeCategory createDefault(GTRecipeType type) {
        return new GTRecipeCategory(type.id, () -> type, true);
    }

    public GTRecipeType getRecipeType() {
        return recipeType.get();
    }

    public boolean isDefault() {
        return isDefault;
    }

    public String getLanguageKey() {
        return id.toLanguageKey(isDefault ? "recipe_type" : "recipe_category");
    }

    public Component getName() {
        return Component.translatable(getLanguageKey());
    }
}
