package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.api.sound.SoundEntry;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeType;

import org.jetbrains.annotations.Nullable;

import java.util.Map;

/** The registered recipe type and its native GT metadata, independent of machine lookup and UI. */
public final class GTRecipeType implements RecipeType<GTRecipe> {

    public static final String LANGUAGE_KEY_PATH = "recipe_type";

    public final ResourceLocation id;
    public final String group;

    private final GTRecipeSerializer serializer;
    private final GTRecipeCategory category;
    private final Map<RecipeCapability<?>, Integer> maxInputs;
    private final Map<RecipeCapability<?>, Integer> maxOutputs;
    private final int defaultDuration;
    private final EnergyStack defaultEUt;
    private final @Nullable Holder<SoundEntry> sound;

    public GTRecipeType(ResourceLocation id, String group, GTRecipeSerializer serializer,
                        Map<RecipeCapability<?>, Integer> maxInputs, Map<RecipeCapability<?>, Integer> maxOutputs,
                        int defaultDuration, EnergyStack defaultEUt, @Nullable Holder<SoundEntry> sound) {
        this.id = id;
        this.group = group;
        this.serializer = serializer;
        this.maxInputs = Map.copyOf(maxInputs);
        this.maxOutputs = Map.copyOf(maxOutputs);
        this.defaultDuration = defaultDuration;
        this.defaultEUt = defaultEUt;
        this.sound = sound;
        this.category = GTRecipeCategory.createDefault(this);
    }

    public ResourceLocation getId() {
        return id;
    }

    public ResourceKey<RecipeType<?>> getKey() {
        return ResourceKey.create(Registries.RECIPE_TYPE, id);
    }

    public GTRecipeSerializer getSerializer() {
        return serializer;
    }

    public GTRecipeCategory getCategory() {
        return category;
    }

    public int getMaxInputs(RecipeCapability<?> capability) {
        return maxInputs.getOrDefault(capability, 0);
    }

    public int getMaxOutputs(RecipeCapability<?> capability) {
        return maxOutputs.getOrDefault(capability, 0);
    }

    public int getMaxSlots(RecipeCapability<?> capability, IO io) {
        return io == IO.IN ? getMaxInputs(capability) : getMaxOutputs(capability);
    }

    /** Native builder preset, not a fallback for absent serialized duration. */
    public int getDefaultDuration() {
        return defaultDuration;
    }

    /** Native builder preset, not a fallback for absent serialized energy inputs. */
    public EnergyStack getDefaultEUt() {
        return defaultEUt;
    }

    public @Nullable Holder<SoundEntry> getSound() {
        return sound;
    }

    public String getTranslationKey() {
        return id.toLanguageKey(LANGUAGE_KEY_PATH);
    }

    public Component getName() {
        return Component.translatable(getTranslationKey());
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
