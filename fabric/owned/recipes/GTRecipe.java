package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import com.gregtechceu.gtceu.fabric.registry.FabricRecipeRegistries;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The data for a GT machine recipe, not a vanilla grid recipe. */
public final class GTRecipe implements Recipe<RecipeInput> {

    public final GTRecipeType recipeType;
    private @Nullable ResourceLocation id;
    public final Map<RecipeCapability<?>, List<Content>> inputs;
    public final Map<RecipeCapability<?>, List<Content>> outputs;
    public final Map<RecipeCapability<?>, List<Content>> tickInputs;
    public final Map<RecipeCapability<?>, List<Content>> tickOutputs;
    public final Map<RecipeCapability<?>, ChanceLogic> inputChanceLogics;
    public final Map<RecipeCapability<?>, ChanceLogic> outputChanceLogics;
    public final Map<RecipeCapability<?>, ChanceLogic> tickInputChanceLogics;
    public final Map<RecipeCapability<?>, ChanceLogic> tickOutputChanceLogics;
    public final List<RecipeCondition<?>> conditions;
    public final CompoundTag data;
    public final int duration;
    public final int parallels;
    public final int subtickParallels;
    public final int batchParallels;
    public final GTRecipeCategory recipeCategory;
    public final int groupColor;
    public final boolean keepSpoilingProgress;

    GTRecipe(GTRecipeType type, @Nullable ResourceLocation id, GTRecipeSerializer.RecipeIO io,
             List<RecipeCondition<?>> conditions, CompoundTag data, int duration,
             GTRecipeSerializer.RecipeParallels parallels, GTRecipeCategory category,
             int groupColor, boolean keepSpoilingProgress) {
        this.recipeType = type;
        this.id = id;
        this.inputs = copyContents(io.inputs());
        this.outputs = copyContents(io.outputs());
        this.tickInputs = copyContents(io.tickInputs());
        this.tickOutputs = copyContents(io.tickOutputs());
        this.inputChanceLogics = Map.copyOf(io.inputChanceLogics());
        this.outputChanceLogics = Map.copyOf(io.outputChanceLogics());
        this.tickInputChanceLogics = Map.copyOf(io.tickInputChanceLogics());
        this.tickOutputChanceLogics = Map.copyOf(io.tickOutputChanceLogics());
        this.conditions = List.copyOf(conditions);
        this.data = data.copy();
        this.duration = duration;
        this.parallels = parallels.parallels();
        this.subtickParallels = parallels.subtickParallels();
        this.batchParallels = parallels.batchParallels();
        this.recipeCategory = category;
        this.groupColor = groupColor;
        this.keepSpoilingProgress = keepSpoilingProgress;
    }

    private static Map<RecipeCapability<?>, List<Content>> copyContents(Map<RecipeCapability<?>, List<Content>> map) {
        Map<RecipeCapability<?>, List<Content>> copy = new java.util.LinkedHashMap<>();
        map.forEach((capability, contents) -> copy.put(capability, List.copyOf(contents)));
        return java.util.Collections.unmodifiableMap(copy);
    }

    public @Nullable ResourceLocation getId() {
        return id;
    }

    public void setId(ResourceLocation id) {
        this.id = Objects.requireNonNull(id);
    }

    public GTRecipeSerializer.RecipeIO getRecipeIO() {
        return new GTRecipeSerializer.RecipeIO(inputs, outputs, tickInputs, tickOutputs,
                inputChanceLogics, outputChanceLogics, tickInputChanceLogics, tickOutputChanceLogics);
    }

    public List<Content> getInputContents(RecipeCapability<?> capability) {
        return inputs.getOrDefault(capability, List.of());
    }

    public List<Content> getOutputContents(RecipeCapability<?> capability) {
        return outputs.getOrDefault(capability, List.of());
    }

    public List<Content> getTickInputContents(RecipeCapability<?> capability) {
        return tickInputs.getOrDefault(capability, List.of());
    }

    public List<Content> getTickOutputContents(RecipeCapability<?> capability) {
        return tickOutputs.getOrDefault(capability, List.of());
    }

    public EnergyStack getInputEUt() {
        return calculateEUt(getTickInputContents(FabricRecipeRegistries.EU.get()));
    }

    public EnergyStack getOutputEUt() {
        return calculateEUt(getTickOutputContents(FabricRecipeRegistries.EU.get()));
    }

    private static EnergyStack calculateEUt(List<Content> contents) {
        if (contents.isEmpty()) return EnergyStack.EMPTY;
        long voltage = 0, amperage = 0;
        for (Content content : contents) {
            EnergyStack stack = FabricRecipeRegistries.EU.get().of(content.content());
            voltage += stack.voltage();
            amperage += stack.amperage();
        }
        return new EnergyStack(voltage, amperage);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return recipeType.getSerializer();
    }

    @Override
    public GTRecipeType getType() {
        return recipeType;
    }

    // Like native GTRecipe, never let the vanilla crafting inventory run a machine recipe.
    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }
}
