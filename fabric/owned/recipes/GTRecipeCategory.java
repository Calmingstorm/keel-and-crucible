package com.gregtechceu.gtceu.api.recipe.category;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import java.util.List;

/** A recipe category with its own registry identity and an owning GT recipe type. */
public final class GTRecipeCategory {

    public final ResourceLocation id;
    private final GTRecipeType recipeType;
    private final boolean isDefault;
    private final boolean xeiVisible;

    private GTRecipeCategory(ResourceLocation id, GTRecipeType recipeType, boolean isDefault, boolean xeiVisible) {
        this.id = id;
        this.recipeType = recipeType;
        this.isDefault = isDefault;
        this.xeiVisible = xeiVisible;
    }

    public static GTRecipeCategory createDefault(GTRecipeType recipeType) {
        return new GTRecipeCategory(recipeType.id, recipeType, true, true);
    }

    public static GTRecipeCategory create(ResourceLocation id, GTRecipeType recipeType) {
        return new GTRecipeCategory(id, recipeType, false, true);
    }

    public ResourceLocation getId() {
        return id;
    }

    public GTRecipeType getRecipeType() {
        return recipeType;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public boolean isXEIVisible() {
        return xeiVisible;
    }

    public String getLanguageKey() {
        return isDefault ? recipeType.getTranslationKey() : id.toLanguageKey("recipe_category");
    }

    public Component getName() {
        return Component.translatable(getLanguageKey());
    }

    /** Read the manager's current snapshot rather than retaining recipes across reloads. */
    public List<RecipeHolder<GTRecipe>> getRecipes(RecipeManager manager) {
        return manager.getAllRecipesFor(recipeType).stream()
                .filter(holder -> equals(holder.value().recipeCategory))
                .toList();
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        return obj instanceof GTRecipeCategory category && id.equals(category.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "GTRecipeCategory{%s}".formatted(id);
    }
}
