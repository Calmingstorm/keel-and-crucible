package com.gregtechceu.gtceu.api.recipe;

import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.category.GTRecipeCategory;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.EnergyStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/** A registered machine recipe, not a vanilla crafting or recipe-book entry. */
public final class GTRecipe implements Recipe<RecipeInput> {

    public final GTRecipeType recipeType;
    public final GTRecipeCategory recipeCategory;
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
    public final int groupColor;
    public final boolean keepSpoilingProgress;

    // The native holder owns identity. This is only for standalone framing and callers of the GT indexes.
    private @Nullable Identifier id;

    public GTRecipe(GTRecipeType recipeType, RecipeIO io, List<RecipeCondition<?>> conditions, CompoundTag data,
                    int duration, GTRecipeSerializer.RecipeParallels parallels, GTRecipeCategory recipeCategory,
                    int groupColor, boolean keepSpoilingProgress) {
        this.recipeType = Objects.requireNonNull(recipeType);
        this.recipeCategory = Objects.requireNonNull(recipeCategory);
        if (recipeCategory.getRecipeType() != recipeType) {
            throw new IllegalArgumentException("Recipe category " + recipeCategory.id + " is not for " + recipeType);
        }
        if (duration < 0) throw new IllegalArgumentException("Negative GT recipe duration: " + duration);
        this.inputs = io.inputs();
        this.outputs = io.outputs();
        this.tickInputs = io.tickInputs();
        this.tickOutputs = io.tickOutputs();
        this.inputChanceLogics = io.inputChanceLogics();
        this.outputChanceLogics = io.outputChanceLogics();
        this.tickInputChanceLogics = io.tickInputChanceLogics();
        this.tickOutputChanceLogics = io.tickOutputChanceLogics();
        this.conditions = List.copyOf(conditions);
        this.data = data.copy();
        this.duration = duration;
        this.parallels = parallels.parallels();
        this.subtickParallels = parallels.subtickParallels();
        this.batchParallels = parallels.batchParallels();
        this.groupColor = groupColor;
        this.keepSpoilingProgress = keepSpoilingProgress;
    }

    public @Nullable Identifier getId() {
        return id;
    }

    public void setId(Identifier id) {
        if (this.id != null && !this.id.equals(id)) throw new IllegalStateException("Recipe ID is already bound");
        this.id = Objects.requireNonNull(id);
    }

    public RecipeIO getRecipeIO() {
        return new RecipeIO(inputs, outputs, tickInputs, tickOutputs, inputChanceLogics, outputChanceLogics,
                tickInputChanceLogics, tickOutputChanceLogics);
    }

    public EnergyStack getInputEUt() {
        return calculateEUt(tickInputs);
    }

    public EnergyStack getOutputEUt() {
        return calculateEUt(tickOutputs);
    }

    private static EnergyStack calculateEUt(Map<RecipeCapability<?>, List<Content>> side) {
        var entries = side.get(EURecipeCapability.CAP);
        if (entries == null) return EnergyStack.EMPTY;
        long voltage = 0;
        long amperage = 0;
        for (Content content : entries) {
            EnergyStack stack = EURecipeCapability.CAP.of(content.content());
            voltage += stack.voltage();
            amperage += stack.amperage();
        }
        return new EnergyStack(voltage, amperage);
    }

    @Override
    public GTRecipeType getType() {
        return recipeType;
    }

    @Override
    public RecipeSerializer<GTRecipe> getSerializer() {
        return recipeType.getSerializer();
    }

    @Override
    public boolean matches(RecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(RecipeInput input) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public String group() {
        return "";
    }

    @Override
    public PlacementInfo placementInfo() {
        return PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public RecipeBookCategory recipeBookCategory() {
        // The interface requires a category, but special recipes have no vanilla displays.
        return RecipeBookCategories.CRAFTING_MISC;
    }
}
